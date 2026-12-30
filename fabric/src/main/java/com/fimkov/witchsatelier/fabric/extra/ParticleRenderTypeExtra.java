package com.fimkov.witchsatelier.fabric.extra;


/** Whether a sheet of particles is drawn after the translucent terrain, as they all are in the game itself. */
public interface ParticleRenderTypeExtra {
    default boolean isTranslucent() { return true; }
}
