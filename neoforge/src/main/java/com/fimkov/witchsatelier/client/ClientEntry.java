package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.dev.SmokeClient;
import com.fimkov.witchsatelier.client.dev.VisualCheck;
import com.fimkov.witchsatelier.client.portal.GapModel;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ModelEvent;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** The client half on NeoForge: the settings screen in the mod list, and what only NeoForge's client asks for. */
@Mod(value = WitchsAtelier.MODID, dist = Dist.CLIENT)
public final class ClientEntry {
    public ClientEntry(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        if (System.getProperty("witchsatelier.visualcheck") != null) VisualCheck.init();
        if (System.getProperty("witchsatelier.smoke") != null) SmokeClient.init();
        Events.on(ModelEvent.ModifyBakingResult.class, GapModel::wrap);
        // an opened window's wall, hit from behind: vanilla asks its shape with no one in it (empty there) for the
        // crack particles and fails on an empty shape, so the wall makes no cracks rather than crash the game
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerBlock(new IClientBlockExtensions() {
            @Override
            public boolean addHitEffects(BlockState state, Level level, HitResult target, ParticleEngine manager) {
                return target instanceof BlockHitResult hit && state.getShape(level, hit.getBlockPos()).isEmpty();
            }
        }, ModBlocks.WINDOWWAY_GAP.get()));
    }
}
