package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import com.fimkov.witchsatelier.platform.event.BlockEvent;
import com.fimkov.witchsatelier.platform.event.ChunkEvent;
import com.fimkov.witchsatelier.platform.event.EntityAttributeCreationEvent;
import com.fimkov.witchsatelier.platform.event.EntityJoinLevelEvent;
import com.fimkov.witchsatelier.platform.event.EntityLeaveLevelEvent;
import com.fimkov.witchsatelier.platform.event.EntityTickEvent;
import com.fimkov.witchsatelier.platform.event.ExplosionEvent;
import com.fimkov.witchsatelier.platform.event.ItemTossEvent;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import com.fimkov.witchsatelier.platform.event.LivingChangeTargetEvent;
import com.fimkov.witchsatelier.platform.event.LivingDamageEvent;
import com.fimkov.witchsatelier.platform.event.LivingDeathEvent;
import com.fimkov.witchsatelier.platform.event.LivingDropsEvent;
import com.fimkov.witchsatelier.platform.event.LivingEntityUseItemEvent;
import com.fimkov.witchsatelier.platform.event.LivingExperienceDropEvent;
import com.fimkov.witchsatelier.platform.event.LivingFallEvent;
import com.fimkov.witchsatelier.platform.event.LivingHealEvent;
import com.fimkov.witchsatelier.platform.event.LivingIncomingDamageEvent;
import com.fimkov.witchsatelier.platform.event.PistonEvent;
import com.fimkov.witchsatelier.platform.event.PlayLevelSoundEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.PlayerSetSpawnEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import com.fimkov.witchsatelier.platform.event.ProjectileImpactEvent;
import com.fimkov.witchsatelier.platform.event.RegisterBrewingRecipesEvent;
import com.fimkov.witchsatelier.platform.event.RegisterCommandsEvent;
import com.fimkov.witchsatelier.platform.event.RegisterSpawnPlacementsEvent;
import com.fimkov.witchsatelier.platform.event.ServerAboutToStartEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppingEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;
import com.fimkov.witchsatelier.platform.event.SetupEvent;
import com.fimkov.witchsatelier.platform.event.VanillaGameEvent;
import com.fimkov.witchsatelier.platform.event.VillagerTradesEvent;
import com.fimkov.witchsatelier.platform.event.WandererTradesEvent;
import com.fimkov.witchsatelier.platform.TriState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

/** The events both sides have. */
final class CommonBindings extends Bindings {
    CommonBindings() {
        bind(AttackEntityEvent.class, net.neoforged.neoforge.event.entity.player.AttackEntityEvent.class, n -> new AttackEntityEvent(n.getEntity(), n.getTarget()));
        bind(BlockDropsEvent.class, net.neoforged.neoforge.event.level.BlockDropsEvent.class, n -> new BlockDropsEvent(n.getLevel(), n.getPos(), n.getState(), n.getDrops(), n.getDroppedExperience()), (o, n) -> { n.setDroppedExperience(o.getDroppedExperience()); });
        bind(BlockEvent.BreakEvent.class, net.neoforged.neoforge.event.level.BlockEvent.BreakEvent.class, n -> new BlockEvent.BreakEvent(n.getLevel(), n.getPos(), n.getState(), n.getPlayer()));
        bind(ChunkEvent.Load.class, net.neoforged.neoforge.event.level.ChunkEvent.Load.class, n -> new ChunkEvent.Load(n.getLevel(), n.getChunk()));
        bind(EntityJoinLevelEvent.class, net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, n -> new EntityJoinLevelEvent(n.getEntity(), n.getLevel(), n.loadedFromDisk()));
        bind(EntityLeaveLevelEvent.class, net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent.class, n -> new EntityLeaveLevelEvent(n.getEntity(), n.getLevel()));
        bind(EntityTickEvent.Pre.class, net.neoforged.neoforge.event.tick.EntityTickEvent.Pre.class, n -> new EntityTickEvent.Pre(n.getEntity()));
        bind(EntityTickEvent.Post.class, net.neoforged.neoforge.event.tick.EntityTickEvent.Post.class, n -> new EntityTickEvent.Post(n.getEntity()));
        bind(ExplosionEvent.Detonate.class, net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class, n -> new ExplosionEvent.Detonate(n.getLevel(), n.getExplosion(), n.getAffectedBlocks()));
        bind(ItemTossEvent.class, net.neoforged.neoforge.event.entity.item.ItemTossEvent.class, n -> new ItemTossEvent(n.getEntity(), n.getPlayer()));
        bind(LevelEvent.Load.class, net.neoforged.neoforge.event.level.LevelEvent.Load.class, n -> new LevelEvent.Load(n.getLevel()));
        bind(LevelEvent.Unload.class, net.neoforged.neoforge.event.level.LevelEvent.Unload.class, n -> new LevelEvent.Unload(n.getLevel()));
        bind(LevelTickEvent.Post.class, net.neoforged.neoforge.event.tick.LevelTickEvent.Post.class, n -> new LevelTickEvent.Post(n.getLevel()));
        bind(LivingChangeTargetEvent.class, net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent.class, n -> new LivingChangeTargetEvent(n.getEntity(), n.getNewAboutToBeSetTarget()));
        bind(LivingDamageEvent.Pre.class, net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre.class, n -> new LivingDamageEvent.Pre(n.getEntity(), n.getSource(), n.getNewDamage()), (o, n) -> { n.setNewDamage(o.getNewDamage()); });
        bind(LivingDamageEvent.Post.class, net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, n -> new LivingDamageEvent.Post(n.getEntity(), n.getSource(), n.getNewDamage()));
        bind(LivingDeathEvent.class, net.neoforged.neoforge.event.entity.living.LivingDeathEvent.class, n -> new LivingDeathEvent(n.getEntity(), n.getSource()));
        bind(LivingDropsEvent.class, net.neoforged.neoforge.event.entity.living.LivingDropsEvent.class, n -> new LivingDropsEvent(n.getEntity(), n.getSource(), n.getDrops()));
        bind(LivingEntityUseItemEvent.Start.class, net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class, n -> new LivingEntityUseItemEvent.Start(n.getEntity(), n.getItem()));
        bind(LivingEntityUseItemEvent.Finish.class, net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish.class, n -> new LivingEntityUseItemEvent.Finish(n.getEntity(), n.getItem()));
        bind(LivingExperienceDropEvent.class, net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent.class, n -> new LivingExperienceDropEvent(n.getEntity(), n.getDroppedExperience()), (o, n) -> { n.setDroppedExperience(o.getDroppedExperience()); });
        bind(LivingFallEvent.class, net.neoforged.neoforge.event.entity.living.LivingFallEvent.class, n -> new LivingFallEvent(n.getEntity(), n.getDistance()), (o, n) -> { n.setDistance(o.getDistance()); });
        bind(LivingHealEvent.class, net.neoforged.neoforge.event.entity.living.LivingHealEvent.class, n -> new LivingHealEvent(n.getEntity(), n.getAmount()));
        bind(LivingIncomingDamageEvent.class, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, n -> new LivingIncomingDamageEvent(n.getEntity(), n.getSource(), n.getAmount()));
        bind(PistonEvent.Post.class, net.neoforged.neoforge.event.level.PistonEvent.Post.class, n -> new PistonEvent.Post(n.getLevel(), n.getPos(), n.getDirection()));
        bind(PlayLevelSoundEvent.AtEntity.class, net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity.class, n -> new PlayLevelSoundEvent.AtEntity(n.getLevel(), n.getEntity(), n.getSound(), n.getSource(), n.getNewVolume(), n.getNewPitch()));
        bind(PlayLevelSoundEvent.AtPosition.class, net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition.class, n -> new PlayLevelSoundEvent.AtPosition(n.getLevel(), n.getPosition(), n.getSound(), n.getSource(), n.getNewVolume(), n.getNewPitch()));
        bind(PlayerEvent.Clone.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone.class, n -> new PlayerEvent.Clone(n.getEntity(), n.getOriginal(), n.isWasDeath()));
        bind(PlayerEvent.PlayerChangedDimensionEvent.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent.class, n -> new PlayerEvent.PlayerChangedDimensionEvent(n.getEntity()));
        bind(PlayerEvent.PlayerLoggedInEvent.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, n -> new PlayerEvent.PlayerLoggedInEvent(n.getEntity()));
        bind(PlayerEvent.PlayerLoggedOutEvent.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class, n -> new PlayerEvent.PlayerLoggedOutEvent(n.getEntity()));
        bind(PlayerEvent.PlayerRespawnEvent.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class, n -> new PlayerEvent.PlayerRespawnEvent(n.getEntity()));
        bind(PlayerEvent.StartTracking.class, net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking.class, n -> new PlayerEvent.StartTracking(n.getEntity(), n.getTarget()));
        bind(PlayerSetSpawnEvent.class, net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent.class, n -> new PlayerSetSpawnEvent(n.getEntity(), n.getSpawnLevel(), n.getNewSpawn(), n.isForced()));
        bind(PlayerTickEvent.Post.class, net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, n -> new PlayerTickEvent.Post(n.getEntity()));
        bind(ProjectileImpactEvent.class, net.neoforged.neoforge.event.entity.ProjectileImpactEvent.class, n -> new ProjectileImpactEvent(n.getProjectile(), n.getRayTraceResult()));
        bind(RegisterCommandsEvent.class, net.neoforged.neoforge.event.RegisterCommandsEvent.class, n -> new RegisterCommandsEvent(n.getDispatcher()));
        bind(ServerAboutToStartEvent.class, net.neoforged.neoforge.event.server.ServerAboutToStartEvent.class, n -> new ServerAboutToStartEvent(n.getServer()));
        bind(ServerStoppedEvent.class, net.neoforged.neoforge.event.server.ServerStoppedEvent.class, n -> new ServerStoppedEvent(n.getServer()));
        bind(ServerStoppingEvent.class, net.neoforged.neoforge.event.server.ServerStoppingEvent.class, n -> new ServerStoppingEvent(n.getServer()));
        bind(ServerTickEvent.Post.class, net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, n -> new ServerTickEvent.Post(n.getServer()));
        bind(VanillaGameEvent.class, net.neoforged.neoforge.event.VanillaGameEvent.class, n -> new VanillaGameEvent(n.getLevel(), n.getVanillaEvent(), n.getEventPosition(), n.getContext()));
        bind(PlayerInteractEvent.RightClickItem.class, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem.class, n -> new PlayerInteractEvent.RightClickItem(n.getEntity(), n.getHand()), (o, n) -> n.setCancellationResult(o.getCancellationResult()));
        bind(PlayerInteractEvent.RightClickBlock.class, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, n -> {
            var o = new PlayerInteractEvent.RightClickBlock(n.getEntity(), n.getHand(), n.getHitVec());
            o.setUseBlock(ours(n.getUseBlock()));
            o.setUseItem(ours(n.getUseItem()));
            return o;
        }, (o, n) -> {
            n.setCancellationResult(o.getCancellationResult());
            n.setUseBlock(theirs(o.getUseBlock()));
            n.setUseItem(theirs(o.getUseItem()));
        });
        bind(PlayerInteractEvent.LeftClickBlock.class, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.class, n -> new PlayerInteractEvent.LeftClickBlock(n.getEntity(), n.getPos(), n.getFace()));
        bind(PlayerInteractEvent.EntityInteract.class, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract.class, n -> new PlayerInteractEvent.EntityInteract(n.getEntity(), n.getHand(), n.getTarget()), (o, n) -> n.setCancellationResult(o.getCancellationResult()));
        bind(PlayerInteractEvent.EntityInteractSpecific.class, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific.class, n -> new PlayerInteractEvent.EntityInteractSpecific(n.getEntity(), n.getHand(), n.getTarget()), (o, n) -> n.setCancellationResult(o.getCancellationResult()));
        bind(SetupEvent.Common.class, FMLCommonSetupEvent.class, n -> n::enqueueWork);
        bind(EntityAttributeCreationEvent.class, net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent.class, n -> n::put);
        bind(RegisterSpawnPlacementsEvent.class, net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.class, n -> new RegisterSpawnPlacementsEvent() {
            @Override
            public <T extends Mob> void register(EntityType<T> type, SpawnPlacementType where, Heightmap.Types on, SpawnPlacements.SpawnPredicate<T> when) {
                n.register(type, where, on, when, net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
        bind(VillagerTradesEvent.class, net.neoforged.neoforge.event.village.VillagerTradesEvent.class, n -> new VillagerTradesEvent(n.getType(), level -> n.getTrades().get(level)));
        bind(WandererTradesEvent.class, net.neoforged.neoforge.event.village.WandererTradesEvent.class, n -> new WandererTradesEvent(n.getGenericTrades(), n.getRareTrades()));
        bind(RegisterBrewingRecipesEvent.class, net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent.class, n -> (bottle, added, brew) ->
                n.getBuilder().addRecipe(bottle.isComponentsPatchEmpty() ? Ingredient.of(bottle.getItem()) : DataComponentIngredient.of(false, bottle), added, brew));
    }

    static TriState ours(net.neoforged.neoforge.common.util.TriState t) { return TriState.valueOf(t.name()); }

    static net.neoforged.neoforge.common.util.TriState theirs(TriState t) { return net.neoforged.neoforge.common.util.TriState.valueOf(t.name()); }
}
