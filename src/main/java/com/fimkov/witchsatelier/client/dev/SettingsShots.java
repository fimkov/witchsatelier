package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

import java.util.List;

/** The settings screens from the mod list: the start page and the client section. */
final class SettingsShots {
    private SettingsShots() {}

    static List<VisualCheck.Shot> shots() {
        Vec3 eye = new Vec3(0.5, 223.6, 7.5);
        return List.of(new VisualCheck.Shot("settings_main", 40, l -> {}, eye, 180, 8, true),
                new VisualCheck.Shot("settings_client", 40, l -> {}, eye, 180, 8, true));
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("settings_");
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now) {
        boolean section = now.name().equals("settings_client");
        if (section ? mc.screen instanceof ConfigurationScreen.ConfigurationSectionScreen : mc.screen instanceof ConfigurationScreen) return;
        var mod = ModList.get().getModContainerById(WitchsAtelier.MODID).orElseThrow();
        ConfigurationScreen main = new ConfigurationScreen(mod, null);
        if (!section) { mc.setScreen(main); return; }
        ModConfig client = ModConfigs.getModConfigs(WitchsAtelier.MODID).stream().filter(c -> c.getType() == ModConfig.Type.CLIENT).findFirst().orElseThrow();
        mc.setScreen(new ConfigurationScreen.ConfigurationSectionScreen(main, ModConfig.Type.CLIENT, client, Component.translatable("witchsatelier.configuration.section.witchsatelier.client.toml.title")));
    }
}
