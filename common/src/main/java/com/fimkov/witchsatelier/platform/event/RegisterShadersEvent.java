package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.IOException;
import java.util.function.Consumer;

/** The mod's shaders are loaded, now and whenever the resources are. */
public interface RegisterShadersEvent {
    ResourceProvider getResourceProvider();

    void registerShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loaded) throws IOException;
}
