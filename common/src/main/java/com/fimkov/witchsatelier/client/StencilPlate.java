package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.SlotTrace;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.StencilItem;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * A stencil over what is drawn on, in the world or on a page: it floats after the look, turns to its ring, springs down flat
 * when it is pressed on, and hops off again when its slots are full of ink. Lengths are the surface's own.
 */
final class StencilPlate {
    /** How far the copper goes beyond the unit the sign is drawn in. */
    static final double EDGE = 56 / 38.0;

    StencilItem item;
    /** Where it is meant to be; {@code turn} is the way its top points. */
    Pt at = new Pt(0, 0);
    double turn = Math.PI / 2, size;
    boolean pinned, shown;
    SlotTrace trace;
    /** The line under way goes along the slots; once the plate is off, it lays no more ink. */
    boolean guided;

    // as it is seen
    double x, y, angle, wide;
    /** Height over the surface (1 as it floats, 0 pressed on) and how much of it is there. */
    float lift = 1, liftSpeed, there;
    private double angleSpeed, wideSpeed;
    /** Hopping off: seconds since, or under 0. */
    float off = -1;
    private boolean placed;

    void take(StencilItem now) {
        if (now == item) return;
        item = now;
        pinned = false;
        trace = null;
        off = -1;
        placed = false;
        there = 0;
    }

    void press(Pt where) {
        at = where;
        pinned = true;
        off = -1;
        List<List<Pt>> lines = new ArrayList<>();
        for (List<Pt> s : item.slots()) {
            List<Pt> l = new ArrayList<>(s.size());
            for (Pt p : s) l.add(p.rotate(turn - Math.PI / 2).scale(size).plus(at));
            lines.add(l);
        }
        trace = new SlotTrace(lines, size);
    }

    void release() {
        pinned = false;
        trace = null;
    }

    /** All its slots are full: it comes off by itself. */
    void finished() {
        release();
        off = 0;
    }

    /** Wanted again while it still hops off: it is back at once. */
    void again() {
        if (off < 0) return;
        off = -1;
        there = 0;
        placed = false;
        shown = true;
    }

    boolean covers(Pt p) {
        Pt d = new Pt(p.x() - at.x(), p.y() - at.y()).rotate(Math.PI / 2 - turn);
        double half = size * EDGE;
        return Math.abs(d.x()) <= half && Math.abs(d.y()) <= half;
    }

    /** One frame on. */
    void move(float dt) {
        dt = Math.min(dt, 0.1f);
        if (!shown && off < 0) {
            there = Math.max(0, there - dt * 8);
            if (there == 0) placed = false;
            return;
        }
        if (off >= 0) {
            off += dt;
            lift = 3.2f * Mth.sin(Math.min(1, off / 0.42f) * Mth.HALF_PI);
            there = 1 - Mth.clamp((off - 0.16f) / 0.26f, 0, 1);
            angle += dt * 1.1 * (1 - off);
            if (off > 0.45f) {
                off = -1;
                there = 0;
                placed = false;
            }
            return;
        }
        if (!placed) {
            placed = true;
            x = at.x();
            y = at.y();
            angle = turn;
            wide = size * 0.8;
            lift = 2.2f;
            liftSpeed = 0;
            angleSpeed = wideSpeed = 0;
        }
        there = Math.min(1, there + dt * 9);
        double k = 1 - Math.exp(-dt * (pinned ? 34 : 24));
        x += (at.x() - x) * k;
        y += (at.y() - y) * k;
        for (float left = dt; left > 1e-5f; left -= 0.005f) {
            float h = Math.min(0.005f, left);
            liftSpeed += ((pinned ? 0 : 1) - lift) * 420 * h - liftSpeed * 24 * h;
            lift += liftSpeed * h;
            // (it knocks on the surface, and does not go through it)
            if (pinned && lift < 0) {
                lift = -lift * 0.3f;
                liftSpeed = -liftSpeed * 0.3f;
            }
            double d = Mth.wrapDegrees(Math.toDegrees(turn - angle)) * Mth.DEG_TO_RAD;
            angleSpeed += d * 240 * h - angleSpeed * 21 * h;
            angle += angleSpeed * h;
            wideSpeed += (size - wide) * 380 * h - wideSpeed * 23 * h;
            wide += wideSpeed * h;
        }
        if (pinned && Math.abs(lift) < 0.01f) lift = 0;
    }
}
