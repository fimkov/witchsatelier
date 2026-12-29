package com.fimkov.witchsatelier.fabric.extra;


/** Fabric gives no picture a stencil. */
public interface RenderTargetExtra {
    default boolean isStencilEnabled() { return false; }

    default void enableStencil() {}
}
