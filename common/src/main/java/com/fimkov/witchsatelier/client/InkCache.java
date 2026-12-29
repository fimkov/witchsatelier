package com.fimkov.witchsatelier.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** When the glyph meshes kept on the graphics card ({@link PlateMeshes}, {@link InkMeshes}) are used. */
public final class InkCache {
    private InkCache() {}

    /** Off draws plates and ink per frame as before (a comparison switch for measuring). */
    public static boolean enabled = true;

    private static final MethodHandle SHADOW;

    static {
        MethodHandle h = null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            h = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(instance);
        } catch (Throwable ignored) {
        }
        SHADOW = h;
    }

    /** Iris draws its shadow map with the level's own renderers and stage events: there, everything is drawn per frame. */
    static boolean shadowPass() {
        if (SHADOW == null) return false;
        try {
            return (boolean) SHADOW.invokeExact();
        } catch (Throwable t) {
            return false;
        }
    }
}
