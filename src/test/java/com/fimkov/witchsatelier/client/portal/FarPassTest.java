package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The far side's share of a frame, and the magic drawn into it: carried through the pair and cut to the opening. */
class FarPassTest {
    /** A wall window at the origin facing +z, radius 1.5 (disc 1.38), and its pair at (100, 64, 0) facing +x. */
    private static final PortalFrame NEAR = PortalFrame.of(1, new Vec3(0, 64, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1.5, 2);
    private static final PortalFrame FAR = PortalFrame.of(2, new Vec3(100, 64, 0), new Vec3(0, 1, 0), new Vec3(1, 0, 0), 1.5, 1);
    /** The eye, 4 blocks in front of the near window, looking at it. */
    private static final Vec3 EYE = new Vec3(0, 64, 4);

    private static Matrix4f view() {
        // looking down -z, with a 70 degree tall view
        return new Matrix4f().perspective((float) Math.toRadians(70), 1.6f, 0.05f, 1000f);
    }

    @Test
    void oneDiscAloneKeepsItsWholeShare() {
        FarBudget.Share s = FarBudget.share(0.1, 0, 0.3);
        assertEquals(FarBudget.MAX_QUADS, s.quads());
        assertEquals(FarBudget.RADIUS, s.reach(), 1e-3);
    }

    @Test
    void threeLikeDiscsShareOneFrame() {
        FarBudget.Share s = FarBudget.share(0.05, 0.1, 0.3);
        assertEquals(FarBudget.FRAME_QUADS / 3, s.quads(), 1);
        assertTrue(3 * s.quads() < 3 * FarBudget.MAX_QUADS);
    }

    @Test
    void aSmallDiscBesideALargeOneGetsLittleButNeverNothing() {
        FarBudget.Share small = FarBudget.share(0.0001, 0.5, 0.02);
        assertEquals(FarBudget.MIN_QUADS, small.quads());
        assertEquals(FarBudget.RADIUS * FarBudget.MIN_REACH, small.reach(), 1e-3);
        FarBudget.Share mid = FarBudget.share(0.01, 0.01, FarBudget.FULL_SIZE / 1.25);
        assertEquals(FarBudget.RADIUS * 0.8, mid.reach(), 1e-3);
    }

    @Test
    void aDiscInFrontIsOnScreenWhole() {
        FarBudget.OnScreen s = FarBudget.onScreen(NEAR, NEAR.center().subtract(EYE), NEAR.discRadius(), view());
        assertNotNull(s);
        assertTrue(s.whole());
        assertTrue(s.x0() < 0 && s.x1() > 0 && s.y0() < 0 && s.y1() > 0);
    }

    @Test
    void aDiscBehindTheEyeIsNowhere() {
        // the eye 8 blocks behind the wall, looking away from it
        Vec3 behind = new Vec3(0, 64, -8);
        assertNull(FarBudget.onScreen(NEAR, NEAR.center().subtract(behind), NEAR.discRadius(), view()));
    }

    @Test
    void aDiscHalfOffTheSideIsNotWhole() {
        Vec3 side = new Vec3(-5.6, 64, 4);
        FarBudget.OnScreen s = FarBudget.onScreen(NEAR, NEAR.center().subtract(side), NEAR.discRadius(), view());
        assertNotNull(s);
        assertFalse(s.whole());
        assertEquals(1, s.x1(), 1e-6);
    }

    /** Collects what a clipper hands on. */
    private static final class Out implements VertexConsumer {
        final List<float[]> v = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            v.add(new float[]{x, y, z});
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            colors.add(a << 24 | r << 16 | g << 8 | b);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    private static FarLook.Clipper clipper(Out out) {
        Vec3 c = NEAR.center().subtract(EYE);
        Matrix4f viewProj = view();
        FarSide.Cone cone = new FarSide.Cone(NEAR, c, NEAR.discRadius(), viewProj);
        Matrix3f rot = FarLook.rotation(FAR, NEAR);
        return new FarLook.Clipper(out, rot, cone);
    }

    /** A square of side {@code h * 2} round a far-side point, facing the far window, relative to the far eye. */
    private static void square(VertexConsumer vc, Vec3 at, double h) {
        Vec3 eye = PortalFrame.mapPoint(NEAR, FAR, EYE);
        Vec3 p = at.subtract(eye);
        // in the plane facing the far window (+x): spread along y and z
        double[][] corners = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        for (double[] k : corners) vc.addVertex((float) p.x, (float) (p.y + k[0]), (float) (p.z + k[1])).setColor(255, 200, 100, 255);
    }

    @Test
    void magicStraightOutOfTheFarWindowShowsInTheOpening() {
        Out out = new Out();
        FarLook.Clipper c = clipper(out);
        // three blocks out of the far window, on its axis
        square(c, FAR.center().add(3, 0, 0), 0.1);
        c.flush();
        assertEquals(4, out.v.size());
        // it is carried behind the near disc, on the line from the eye through its middle
        for (float[] q : out.v) {
            Vec3 world = new Vec3(q[0], q[1], q[2]).add(EYE);
            assertEquals(-3, world.z, 0.15);
            assertEquals(64, world.y, 0.15);
        }
        assertEquals(0xFFFFC864, (int) out.colors.get(0));
    }

    @Test
    void magicOffToTheSideOfTheFarWindowIsLeftOut() {
        Out out = new Out();
        FarLook.Clipper c = clipper(out);
        // ten blocks to the side, close to the far window's plane: outside the cone through the opening
        square(c, FAR.center().add(1, 0, 10), 0.2);
        c.flush();
        assertEquals(0, out.v.size());
    }

    @Test
    void magicBehindTheFarWindowIsLeftOut() {
        Out out = new Out();
        FarLook.Clipper c = clipper(out);
        // behind the far wall: it would come out in front of the near disc
        square(c, FAR.center().add(-2, 0, 0), 0.1);
        c.flush();
        assertEquals(0, out.v.size());
    }

    @Test
    void magicAcrossTheRimIsHandedOnWholeForTheCardToCut() {
        // The opening is kept by the card since the far side went to vertex buffers: the screen is cut to the disc's box
        // and the rest of the box made nearer than anything while the far side and its magic draw (FarSide.Opening).
        // The clipper only turns quads round through the pair and leaves out those wholly outside the cone; one across
        // the rim goes on whole, as the far side's own faces do, and is cut there by the card.
        Out out = new Out();
        FarLook.Clipper c = clipper(out);
        // a wide sheet just out of the far window: larger than the opening, so only its middle shows
        square(c, FAR.center().add(0.5, 0, 0), 4);
        c.flush();
        assertEquals(4, out.v.size(), "handed on whole: " + out.v.size());
        Vec3 c0 = NEAR.center();
        double furthest = 0;
        for (float[] q : out.v) {
            Vec3 world = new Vec3(q[0], q[1], q[2]).add(EYE);
            // carried behind the near disc, half a block back, as the far window's front is
            assertEquals(c0.z - 0.5, world.z, 0.15);
            furthest = Math.max(furthest, Math.hypot(world.x - c0.x, world.y - c0.y));
        }
        // its corners lie well past the rim: nothing of it was cut here
        assertTrue(furthest > NEAR.discRadius() * 1.25, "uncut: " + furthest);
    }

    @Test
    void aHeldTorchLightsTheFarSideNearTheWindowOnly() {
        // a torch (14) one block in front of the near disc
        float[] torch = {0, 0, 1, 14};
        int dark = 0;
        int lit = FarLights.lit(dark, torch, 0, 0, -1);
        int block = lit & 0xFFFF;
        assertTrue(block > 0 && block <= 240, "lit: " + block);
        // two blocks away it gives 14 * (1 - 2 / 7.75) of light
        assertEquals((int) (14 * (1 - 2 / FarLights.RANGE) * 16), block);
        assertEquals(dark, FarLights.lit(dark, torch, 0, 0, -9));
        // never darker than the light already there, and the sky's share is kept
        int bright = 15 << 4 | 7 << 20;
        assertEquals(bright, FarLights.lit(bright, torch, 0, 0, -1));
        assertEquals(7 << 20, FarLights.lit(7 << 20, torch, 0, 0, -1) & 0xFFFF0000);
    }
}
