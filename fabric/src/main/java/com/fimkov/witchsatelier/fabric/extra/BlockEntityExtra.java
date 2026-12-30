package com.fimkov.witchsatelier.fabric.extra;


/** A block entity leaves with its chunk; on Fabric it is told so as of any other going. */
public interface BlockEntityExtra {
    default void onChunkUnloaded() {}
}
