package com.fimkov.witchsatelier.client;

import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The soaring pose's lean and leg trail, eased from frame to frame. Both come from how far the witch moved and turned
 * in the last tick, which only changes 20 times a second: drawn raw, the pose of the local witch (whose body turns with
 * the view) jumps from side to side on every tick. Eased by the animation clock, it follows the same aim smoothly.
 */
public final class FlightLean {
    private FlightLean() {}

    /** Per tick, how much of the way to its aim the pose goes. */
    private static final float RATE = 0.35f;
    private static final Map<Entity, float[]> STATE = new WeakHashMap<>();

    /** Eased {trail, lean} toward {@code trail}, {@code lean} at animation time {@code age} (ticks with partial tick). */
    public static float[] ease(Entity e, float age, float trail, float lean) {
        float[] s = STATE.get(e);
        if (s == null) {
            s = new float[] {trail, lean, age};
            STATE.put(e, s);
        }
        float dt = age - s[2];
        // the model is set up several times a frame (body, armour, arms): only time going forward moves the pose
        if (dt > 0) {
            float k = dt > 10 ? 1 : 1 - (float) Math.pow(1 - RATE, dt);
            s[0] += (trail - s[0]) * k;
            s[1] += (lean - s[1]) * k;
            s[2] = age;
        } else if (dt < -10) {
            s[0] = trail;
            s[1] = lean;
            s[2] = age;
        }
        return s;
    }
}
