package com.fimkov.witchsatelier.client;


/** Whether a shader pack draws the world. */
public final class PackDraws {
    private PackDraws() {}

    public static boolean on() {
        return InkMesh.packDraws();
    }

    public static boolean shadow() {
        return InkCache.shadowPass();
    }
}
