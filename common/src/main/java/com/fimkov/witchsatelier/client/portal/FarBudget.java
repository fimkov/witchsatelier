package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.windowway.FarRegion;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * How the far sides drawn into one frame share it. A hall with three windows in view drew three whole far sides, each as
 * if it were alone; now the faces of a frame are shared out by how much of the screen each disc covers, a small disc is
 * drawn less deep, and a disc wholly off screen is not drawn at all.
 */
final class FarBudget {
    private FarBudget() {}

    static final int RADIUS = FarRegion.RADIUS;
    /**
     * At most this many faces a frame for one far side. The far side is drawn from the card a section at a time, and
     * kept inside its disc by the card, so whole sections count, the faces turned away and those past the rim with them.
     */
    static final int MAX_QUADS = 160_000;
    /**
     * What all the far sides of one frame may draw together, shared out by how much of the screen each covers; none
     * gets less than {@link #MIN_QUADS}. One window alone keeps {@link #MAX_QUADS}; three side by side in a hall no longer
     * cost three times that.
     */
    static final int FRAME_QUADS = 240_000, MIN_QUADS = 24_000;
    /**
     * How deep a far side is drawn falls with the size of its disc on screen: one whose radius covers this much of half
     * the screen's height, or more, is drawn {@link #RADIUS} deep, a smaller one less, down to {@link #MIN_REACH} of it.
     */
    static final double FULL_SIZE = 0.25, MIN_REACH = 0.6;

    /** What one far side may draw this frame: how many faces, and how far beyond its far disc. */
    record Share(int quads, float reach) {}

    /**
     * The share of a disc covering {@code area} of the screen (its radius's part of half the screen's height, squared,
     * and less as it is seen edge on) and {@code size} across, while the other far sides of the frame cover {@code others}.
     */
    static Share share(double area, double others, double size) {
        double total = area + others;
        int quads = total <= 0 ? MAX_QUADS : (int) Math.max(MIN_QUADS, Math.min(MAX_QUADS, FRAME_QUADS * area / total));
        double reach = RADIUS * Math.max(MIN_REACH, Math.min(1, size / FULL_SIZE));
        return new Share(quads, (float) reach);
    }

    /** Where a disc lies on screen, in normalised device coordinates clamped to the screen, and whether all of it is on it. */
    record OnScreen(float x0, float y0, float x1, float y1, boolean whole) {}

    /** Where the disc of {@code f} (its centre {@code c} relative to the eye, opened {@code r} wide) lies on screen; null if nowhere. */
    static OnScreen onScreen(PortalFrame f, Vec3 c, double r, Matrix4f viewProj) {
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        org.joml.Vector4f p = new org.joml.Vector4f();
        int seg = 48, behind = 0;
        for (int i = 0; i < seg; i++) {
            double a = i * Math.PI * 2 / seg;
            Vec3 q = c.add(f.u().scale(Math.cos(a) * r)).add(f.v().scale(Math.sin(a) * r));
            viewProj.transform(p.set((float) q.x, (float) q.y, (float) q.z, 1f));
            if (p.w <= 1e-4f) {
                behind++;
                continue;
            }
            float x = p.x / p.w, y = p.y / p.w;
            x0 = Math.min(x0, x); x1 = Math.max(x1, x);
            y0 = Math.min(y0, y); y1 = Math.max(y1, y);
        }
        if (behind == seg) return null;
        // part of the rim lies behind the eye: the disc may cover any of the screen
        if (behind > 0) return new OnScreen(-1, -1, 1, 1, false);
        if (x1 < -1 || x0 > 1 || y1 < -1 || y0 > 1) return null;
        boolean whole = x0 >= -1 && x1 <= 1 && y0 >= -1 && y1 <= 1;
        return new OnScreen(Math.max(-1, x0), Math.max(-1, y0), Math.min(1, x1), Math.min(1, y1), whole);
    }
}
