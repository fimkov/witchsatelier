package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Creatures seen through a window are in sight, though the level renderer never drew them this frame. EntityCulling
 * takes a creature it has not drawn, or cannot see from the eye's own place, for one out of sight and stops ticking it
 * on the client but for its moves: someone on the far side of a window then walks with her legs still, her body
 * left facing the way it last did while her head turns, and her cape hangs frozen. So whatever a window shows is
 * marked seen, for that mod as for the level renderer. Reached by name, so the mod neither needs it nor breaks
 * without it.
 */
final class SeenThrough {
    private SeenThrough() {}

    private static final MethodHandle CULLED, OUT_OF_CAMERA;
    private static final Class<?> CULLABLE;

    static {
        Class<?> c = null;
        MethodHandle culled = null, out = null;
        try {
            c = Class.forName("dev.tr7zw.entityculling.access.Cullable");
            var lookup = MethodHandles.publicLookup();
            culled = lookup.findVirtual(c, "setCulled", MethodType.methodType(void.class, boolean.class));
            out = lookup.findVirtual(c, "setOutOfCamera", MethodType.methodType(void.class, boolean.class));
        } catch (Throwable ignored) {
            c = null;
        }
        CULLABLE = c;
        CULLED = culled;
        OUT_OF_CAMERA = out;
    }

    private static boolean warned;
    /** For the dev checks: leaves the marking out, to see what the culling does without it. */
    private static final boolean OFF = System.getProperty("witchsatelier.fxoff", "").contains("noseen");

    /** Marks {@code e} as in sight this frame. */
    static void seen(Entity e) {
        if (OFF || CULLABLE == null || !CULLABLE.isInstance(e)) return;
        try {
            // not culled: it is also held in sight for a moment, so the culling's own look from here does not undo it
            CULLED.invoke(e, false);
            OUT_OF_CAMERA.invoke(e, false);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                WitchsAtelier.LOGGER.warn("could not mark a creature seen through a window as in sight", t);
            }
        }
    }

    /** Marks whatever stands in front of {@code far}, within {@code radius} of it, as in sight: a picture drawn out of it may show them. */
    static void around(ClientLevel level, PortalFrame far, double radius) {
        if (CULLABLE == null || level == null) return;
        AABB region = new AABB(far.center(), far.center()).inflate(radius);
        for (Entity e : level.getEntities((Entity) null, region, x -> FarSide.inFront(far, x))) seen(e);
    }
}
