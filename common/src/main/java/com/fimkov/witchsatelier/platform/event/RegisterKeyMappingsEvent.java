package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.KeyMapping;

@FunctionalInterface
public interface RegisterKeyMappingsEvent {
    void register(KeyMapping key);
}
