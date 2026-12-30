package com.fimkov.witchsatelier.fabric.extra;

import com.mojang.blaze3d.platform.InputConstants;

/** The key it is bound to now. */
public interface KeyMappingExtra {
    default InputConstants.Key getKey() { throw new AssertionError(); }
}
