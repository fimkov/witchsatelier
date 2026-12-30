package com.fimkov.witchsatelier.platform.event;

import java.util.function.Supplier;
import java.util.Set;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

public final class EntityRenderersEvent {
    private EntityRenderersEvent() {}

    @FunctionalInterface
    public interface RegisterLayerDefinitions {
        void registerLayerDefinition(ModelLayerLocation layer, Supplier<LayerDefinition> definition);
    }

    public interface RegisterRenderers {
        <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> renderer);

        <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> renderer);
    }

    public interface AddLayers {
        Set<PlayerSkin.Model> getSkins();

        @Nullable EntityRenderer<? extends Player> getSkin(PlayerSkin.Model skin);

        EntityRendererProvider.Context getContext();
    }
}
