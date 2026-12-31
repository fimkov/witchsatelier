package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.TriState;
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
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.List;

/** Tells the mod of what happens on either side, as far as Fabric's own events say it; the mixins say the rest. */
final class CommonHooks {
    private CommonHooks() {}

    static void register() {
        once();
        server();
        players();
        clicks();
        beds();
        // told by the mixins
        FabricEvents.told(BlockDropsEvent.class, EntityJoinLevelEvent.class, EntityTickEvent.Pre.class, EntityTickEvent.Post.class, ExplosionEvent.Detonate.class,
                ItemTossEvent.class, LivingChangeTargetEvent.class, LivingDamageEvent.Pre.class, LivingDamageEvent.Post.class, LivingDeathEvent.class, LivingDropsEvent.class,
                LivingEntityUseItemEvent.Start.class, LivingEntityUseItemEvent.Finish.class, LivingExperienceDropEvent.class, LivingFallEvent.class, LivingHealEvent.class,
                LivingIncomingDamageEvent.class, PistonEvent.Post.class, PlayLevelSoundEvent.AtEntity.class, PlayLevelSoundEvent.AtPosition.class, PlayerSetSpawnEvent.class,
                PlayerTickEvent.Post.class, ProjectileImpactEvent.class, VanillaGameEvent.class);
        ServerLifecycleEvents.SERVER_STARTING.register(s -> FabricEvents.nameUntold());
    }

    private static void once() {
        FabricEvents.told(EntityAttributeCreationEvent.class, RegisterSpawnPlacementsEvent.class, RegisterBrewingRecipesEvent.class, SetupEvent.Common.class, RegisterCommandsEvent.class, VillagerTradesEvent.class, WandererTradesEvent.class);
        FabricEvents.tell(EntityAttributeCreationEvent.class, (EntityAttributeCreationEvent) FabricDefaultAttributeRegistry::register);
        FabricEvents.tell(RegisterSpawnPlacementsEvent.class, new RegisterSpawnPlacementsEvent() {
            @Override
            public <T extends Mob> void register(EntityType<T> type, SpawnPlacementType where, Heightmap.Types on, SpawnPlacements.SpawnPredicate<T> when) {
                SpawnPlacements.register(type, where, on, when);
            }
        });
        FabricEvents.tell(RegisterBrewingRecipesEvent.class, (RegisterBrewingRecipesEvent) Brews::add);
        FabricEvents.tell(SetupEvent.Common.class, (SetupEvent.Common) Runnable::run);
        CommandRegistrationCallback.EVENT.register((d, registries, where) -> FabricEvents.tell(new RegisterCommandsEvent(d)));
        List<VillagerTrades.ItemListing> generic = new ArrayList<>(), rare = new ArrayList<>();
        FabricEvents.tell(new WandererTradesEvent(generic, rare));
        TradeOfferHelper.registerWanderingTraderOffers(1, all -> all.addAll(generic));
        TradeOfferHelper.registerWanderingTraderOffers(2, all -> all.addAll(rare));
        for (VillagerProfession who : BuiltInRegistries.VILLAGER_PROFESSION) {
            Map<Integer, List<VillagerTrades.ItemListing>> at = new HashMap<>();
            FabricEvents.tell(new VillagerTradesEvent(who, level -> at.computeIfAbsent(level, k -> new ArrayList<>())));
            at.forEach((level, more) -> TradeOfferHelper.registerVillagerOffers(who, level, all -> all.addAll(more)));
        }
    }

    private static void server() {
        FabricEvents.told(ServerAboutToStartEvent.class, ServerStoppingEvent.class, ServerStoppedEvent.class, ServerTickEvent.Post.class, LevelTickEvent.Post.class,
                LevelEvent.Load.class, LevelEvent.Unload.class, ChunkEvent.Load.class, EntityLeaveLevelEvent.class);
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            FabricPlatform.server = s;
            FabricEvents.tell(new ServerAboutToStartEvent(s));
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> FabricEvents.tell(new ServerStoppingEvent(s)));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            FabricEvents.tell(new ServerStoppedEvent(s));
            FabricPlatform.server = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> FabricEvents.tell(new ServerTickEvent.Post(s)));
        ServerTickEvents.END_WORLD_TICK.register(l -> FabricEvents.tell(new LevelTickEvent.Post(l)));
        ServerWorldEvents.LOAD.register((s, l) -> FabricEvents.tell(new LevelEvent.Load(l)));
        ServerWorldEvents.UNLOAD.register((s, l) -> FabricEvents.tell(new LevelEvent.Unload(l)));
        ServerChunkEvents.CHUNK_LOAD.register((l, c) -> FabricEvents.tell(new ChunkEvent.Load(l, c)));
        ServerEntityEvents.ENTITY_LOAD.register((e, l) -> e.onAddedToLevel());
        ServerEntityEvents.ENTITY_UNLOAD.register((e, l) -> {
            e.onRemovedFromLevel();
            FabricEvents.tell(new EntityLeaveLevelEvent(e, l));
        });
    }

    private static void players() {
        FabricEvents.told(PlayerEvent.PlayerLoggedInEvent.class, PlayerEvent.PlayerLoggedOutEvent.class, PlayerEvent.Clone.class, PlayerEvent.PlayerRespawnEvent.class,
                PlayerEvent.PlayerChangedDimensionEvent.class, PlayerEvent.StartTracking.class);
        ServerPlayerEvents.COPY_FROM.register((was, now, alive) -> FabricEvents.tell(new PlayerEvent.Clone(now, was, !alive)));
        ServerPlayerEvents.AFTER_RESPAWN.register((was, now, alive) -> FabricEvents.tell(new PlayerEvent.PlayerRespawnEvent(now)));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> FabricEvents.tell(new PlayerEvent.PlayerChangedDimensionEvent(p)));
        EntityTrackingEvents.START_TRACKING.register((e, p) -> FabricEvents.tell(new PlayerEvent.StartTracking(p, e)));
    }

    private static void clicks() {
        FabricEvents.told(PlayerInteractEvent.RightClickItem.class, PlayerInteractEvent.RightClickBlock.class, PlayerInteractEvent.LeftClickBlock.class,
                PlayerInteractEvent.EntityInteract.class, PlayerInteractEvent.EntityInteractSpecific.class, AttackEntityEvent.class, BlockEvent.BreakEvent.class);
        UseItemCallback.EVENT.register((p, level, hand) -> {
            var stack = p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(stack);
            var e = FabricEvents.tell(new PlayerInteractEvent.RightClickItem(p, hand));
            return new InteractionResultHolder<>(e.isCanceled() ? off(e) : InteractionResult.PASS, p.getItemInHand(hand));
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) -> {
            var e = FabricEvents.tell(new PlayerInteractEvent.RightClickBlock(p, hand, hit));
            BlockClicks.now(e);
            if (e.isCanceled()) return off(e);
            // called off for both is called off
            return e.getUseBlock() == TriState.FALSE && e.getUseItem() == TriState.FALSE ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((p, level, hand, pos, side) -> FabricEvents.tell(new PlayerInteractEvent.LeftClickBlock(p, pos, side)).isCanceled() ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            // the click on no particular spot is told of where the game does it (PlayerMixin)
            if (hit == null) return InteractionResult.PASS;
            var e = FabricEvents.tell(new PlayerInteractEvent.EntityInteractSpecific(p, hand, target));
            return e.isCanceled() ? off(e) : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, p, pos, state, be) -> !FabricEvents.tell(new BlockEvent.BreakEvent(level, pos, state, p)).isCanceled());
    }

    /** A click called off with no answer of its own: Fabric would take PASS for not called off. */
    private static InteractionResult off(PlayerInteractEvent e) {
        return e.getCancellationResult() == InteractionResult.PASS ? InteractionResult.FAIL : e.getCancellationResult();
    }

    /** Blocks slept on that are none of the game's beds. */
    private static void beds() {
        EntitySleepEvents.ALLOW_BED.register((who, pos, state, vanilla) -> state.getBlock().isBed(state, who.level(), pos, who) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        EntitySleepEvents.SET_BED_OCCUPATION_STATE.register((who, pos, state, occupied) -> {
            if (!state.getBlock().isBed(state, who.level(), pos, who)) return false;
            state.getBlock().setBedOccupied(state, who.level(), pos, who, occupied);
            return true;
        });
    }
}
