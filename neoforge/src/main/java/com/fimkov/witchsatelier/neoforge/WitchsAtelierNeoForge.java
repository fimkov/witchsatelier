package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.compat.SableCompat;
import com.fimkov.witchsatelier.compat.SableShips;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.compat.create.CreateCompat;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.dev.SmokeServer;
import com.fimkov.witchsatelier.gametest.NeoTestLoader;
import com.fimkov.witchsatelier.loot.SpellLootModifier;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.Registrar;
import net.minecraft.core.Registry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Where NeoForge starts the mod. */
@Mod(WitchsAtelier.MODID)
public final class WitchsAtelierNeoForge {
    public WitchsAtelierNeoForge(IEventBus modBus, ModContainer container) {
        NeoEvents.modBus = modBus;
        container.registerConfig(ModConfig.Type.SERVER, SettingsFile.of(ServerConfig.SPEC));
        container.registerConfig(ModConfig.Type.CLIENT, SettingsFile.of(ClientConfig.SPEC));
        if (Platform.INSTANCE.loaded("sable")) Ships.frames = new SableShips();

        WitchsAtelier.init();
        modBus.addListener(WitchsAtelierNeoForge::fill);
        modBus.addListener(NeoNetwork::register);
        NeoPlayerData.TYPES.register(modBus);
        SpellLootModifier.SERIALIZERS.register(modBus);

        if (NeoTestLoader.enabled()) modBus.addListener(NeoTestLoader::registerTanks);
        if (System.getProperty("witchsatelier.smoke") != null && !Platform.INSTANCE.client()) SmokeServer.init();
        if (Platform.INSTANCE.loaded("sable")) {
            try {
                SableCompat.init(modBus);
                WitchsAtelier.LOGGER.info("Sable found: glyph magic moves physics ships too");
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.warn("Sable is installed but its API did not match; ships will not feel glyph magic", t);
            }
        }
        if (Platform.INSTANCE.loaded("create")) {
            try {
                CreateCompat.init(modBus);
                WitchsAtelier.LOGGER.info("Create found: the Glyph Press is added, and Glyph Plates work on contraptions");
            } catch (LinkageError t) {
                WitchsAtelier.LOGGER.warn("Create is installed but its API did not match; there will be no Glyph Press", t);
            }
        }
    }

    private static void fill(RegisterEvent e) {
        for (Registrar<?> r : Registrar.all()) into(e, r);
    }

    private static <R> void into(RegisterEvent e, Registrar<R> r) {
        Registry<R> into = e.getRegistry(r.registry());
        if (into != null) r.fill(into);
    }
}
