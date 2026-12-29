package com.fimkov.witchsatelier;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.block.Starfall;
import com.fimkov.witchsatelier.client.ClientSetup;
import com.fimkov.witchsatelier.compat.SableCompat;
import com.fimkov.witchsatelier.dev.SmokeServer;
import com.fimkov.witchsatelier.entity.StrangerSpawner;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.event.ServerEvents;
import com.fimkov.witchsatelier.glyph.page.DroppedPages;
import com.fimkov.witchsatelier.glyph.page.PageDispensing;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.artifact.DormantEvents;
import com.fimkov.witchsatelier.item.attire.WitchAttire;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.loot.SpellLootModifier;
import com.fimkov.witchsatelier.network.ModNetwork;
import com.fimkov.witchsatelier.recipe.ModRecipes;
import com.fimkov.witchsatelier.registry.ModAttachments;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModBrewing;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModFeatures;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.registry.ModStructures;
import com.fimkov.witchsatelier.spell.Airborne;
import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(WitchsAtelier.MODID)
public final class WitchsAtelier {
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final String MODID = "witchsatelier";

    public WitchsAtelier(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
                ServerConfig.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,
                com.fimkov.witchsatelier.config.ClientConfig.SPEC);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.BLOCK_ENTITIES.register(modBus);
        WitchAttire.MATERIALS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModFeatures.FEATURES.register(modBus);
        com.fimkov.witchsatelier.world.labyrinth.Labyrinths.register(modBus, NeoForge.EVENT_BUS);
        ModStructures.TYPES.register(modBus);
        ModStructures.PIECES.register(modBus);
        MagicTrigger.TRIGGERS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        if (com.fimkov.witchsatelier.gametest.TestTanks.enabled()) modBus.addListener(com.fimkov.witchsatelier.gametest.TestTanks::register);
        modBus.addListener(ModEntities::attributes);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(PageDispensing::register));
        modBus.addListener(ModEntities::spawnPlacements);
        NeoForge.EVENT_BUS.addListener(Taboo::onPlayerTick);
        com.fimkov.witchsatelier.item.attire.GearGlyphs.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.windowway.SoundThrough::onSoundAt);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.windowway.SoundThrough::onSoundAtEntity);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.SpellHits::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.SpellHits::onLevelTick);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onLevelTick);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onHeal);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onUseFinish);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onBreak);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.spell.Curses::onLeave);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> com.fimkov.witchsatelier.spell.Curses.onInteract(e));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> com.fimkov.witchsatelier.spell.Curses.onInteract(e));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e) -> com.fimkov.witchsatelier.spell.Curses.onInteract(e));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) -> com.fimkov.witchsatelier.spell.Curses.onInteract(e));
        NeoForge.EVENT_BUS.addListener(Airborne::onPlayerTick);

        if (System.getProperty("witchsatelier.smoke") != null && FMLEnvironment.dist.isDedicatedServer())
            SmokeServer.init();
        NeoForge.EVENT_BUS.addListener(Taboo::onDeath);
        NeoForge.EVENT_BUS.addListener(Taboo::onClone);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.KnightBinding::onUseStart);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.fimkov.witchsatelier.entity.Forgetting::onDamage);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.MemoryFog::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.RiteSession::onTick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, com.fimkov.witchsatelier.entity.RiteSession::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.RiteSession::onLogout);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> com.fimkov.witchsatelier.entity.RiteSession.clear());
        com.fimkov.witchsatelier.entity.Recruitment.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.fimkov.witchsatelier.entity.KnightMoralisEntity::capExperience);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.LabyrinthDragonEntity::onGameEvent);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.entity.LabyrinthDragonEntity::onFall);
        NeoForge.EVENT_BUS.addListener(Witnesses::onTick);
        NeoForge.EVENT_BUS.addListener(Witnesses::onDeath);
        ModItems.ITEMS.register(modBus);
        SpellLootModifier.SERIALIZERS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        ModItems.TABS.register(modBus);
        ModComponents.COMPONENTS.register(modBus);
        ModAttachments.TYPES.register(modBus);
        ModParticles.TYPES.register(modBus);
        modBus.addListener(ModNetwork::register);
        ServerEvents.register(NeoForge.EVENT_BUS);
        com.fimkov.witchsatelier.spell.Mining.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.trade.WandererInkTrades::onTrades);
        NeoForge.EVENT_BUS.addListener(StrangerSpawner::onLevelTick);
        com.fimkov.witchsatelier.entity.BrushbuddyPerch.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.worldgen.StrangerPassage::addToPools);
        com.fimkov.witchsatelier.world.PassageStars.register(modBus, NeoForge.EVENT_BUS);
        com.fimkov.witchsatelier.windowway.WindowwayService.register(modBus);
        com.fimkov.witchsatelier.advancement.Feats.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(DormantEvents::onUseItem);
        NeoForge.EVENT_BUS.addListener(Starfall::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Starfall::onToss);
        NeoForge.EVENT_BUS.addListener(PageService::washBoots);
        NeoForge.EVENT_BUS.addListener(DroppedPages::onTick);
        NeoForge.EVENT_BUS.addListener(com.fimkov.witchsatelier.block.DrawingSheetBlock::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(DroppedPages::onLeave);
        com.fimkov.witchsatelier.glyph.page.PageWake.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(DormantEvents::onUseOnBlock);
        NeoForge.EVENT_BUS.addListener(WitchAttireItem::onChangeTarget);
        com.fimkov.witchsatelier.item.attire.Borrowshade.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(ModBrewing::register);
        if (ModList.get().isLoaded("sable")) {
            try {
                SableCompat.init(modBus);
                LOGGER.info("Sable found: glyph magic moves physics ships too");
            } catch (Throwable t) {
                LOGGER.warn("Sable is installed but its API did not match; ships will not feel glyph magic", t);
            }
        }
        if (ModList.get().isLoaded("create")) {
            try {
                com.fimkov.witchsatelier.compat.create.CreateCompat.init(modBus);
                LOGGER.info("Create found: the Glyph Press is added, and Glyph Plates work on contraptions");
            } catch (LinkageError t) {
                LOGGER.warn("Create is installed but its API did not match; there will be no Glyph Press", t);
            }
        }
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientSetup.init(modBus);
        }
    }
}
