package com.fimkov.witchsatelier.event;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Techniques;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.surface.LiveRelay;
import com.fimkov.witchsatelier.util.TimedBlocks;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.fimkov.witchsatelier.worldgen.WorldGlyphs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.List;

public final class ServerEvents {
    private ServerEvents() {}

    public static void register(IEventBus bus) {
        bus.addListener(ServerEvents::onLevelTick);
        bus.addListener(ServerEvents::onLogin);
        bus.addListener(ServerEvents::onChangeDimension);
        bus.addListener(ServerEvents::onRespawn);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServerEvents::onBreak);
        bus.addListener(ServerEvents::onStopping);
        bus.addListener(ServerEvents::onLogout);
        bus.addListener(ServerEvents::onExplosion);
        bus.addListener(ServerEvents::onPiston);
        bus.addListener(ServerEvents::onLevelUnload);
        bus.addListener(ServerEvents::onDrops);
        bus.addListener((LevelEvent.Load e) -> { if (e.getLevel() instanceof ServerLevel level) TimedBlocks.onLoad(level); });
        bus.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) TimedBlocks.onChunkLoad(level, e.getChunk().getPos());
        });
        // a cloud lasts no longer than its ink: sleeping on one leaves the sleeper's bed their home
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent e) -> {
            if (!e.isForced() && e.getNewSpawn() != null && e.getEntity().level().dimension() == e.getSpawnLevel()
                    && e.getEntity().level().getBlockState(e.getNewSpawn()).is(com.fimkov.witchsatelier.registry.ModBlocks.CLOUD.get())) e.setCanceled(true);
        });
        com.fimkov.witchsatelier.glyph.page.DrawingPoses.register(bus);
        // on both sides: a client's own arrows fly on into a window too
        bus.addListener(com.fimkov.witchsatelier.windowway.ThrownThrough::onImpact);
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> com.fimkov.witchsatelier.windowway.FarView.tick(e.getServer()));
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> com.fimkov.witchsatelier.windowway.FarHands.tick(e.getServer()));
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> com.fimkov.witchsatelier.windowway.MobsSeeThrough.tick(e.getServer()));
    }

    private static void onLevelTick(LevelTickEvent.Post e) {
        if (e.getLevel() instanceof ServerLevel level) {
            GlyphService.tick(level);
            WindowwayService.tick(level);
            com.fimkov.witchsatelier.spell.CloudBed.tick(level);
            TimedBlocks.tick(level);
            WorldGlyphs.tick(level);
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { GlyphService.syncAll(p); WindowwayService.syncTo(p); Techniques.sync(p); }
    }

    private static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { GlyphService.syncAll(p); WindowwayService.syncTo(p); Techniques.sync(p); Tracing.forget(p.getUUID()); LiveRelay.end(p); com.fimkov.witchsatelier.windowway.FarHands.forget(p.getUUID()); }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { GlyphService.syncAll(p); WindowwayService.syncTo(p); Techniques.sync(p); }
    }

    private static void onBreak(BlockEvent.BreakEvent e) {
        if (!e.isCanceled() && e.getLevel() instanceof ServerLevel level) GlyphService.onBlocksRemoved(level, List.of(e.getPos().immutable()));
    }

    /**
     * Blocks a spell or an artifact raised for a while (earth walls, earth rise, pillars, Tent Staff domes, any copy of
     * the ground) drop nothing when broken: no loot, no silk-touch copy, no experience. They are conjured, not mined.
     */
    private static void onDrops(net.neoforged.neoforge.event.level.BlockDropsEvent e) {
        if (!TimedBlocks.isTemporary(e.getLevel(), e.getPos(), e.getState())) return;
        e.getDrops().clear();
        e.setDroppedExperience(0);
        e.setCanceled(true);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        GlyphService.forgetPlayer(e.getEntity().getUUID());
        com.fimkov.witchsatelier.glyph.page.GlyphStamp.forgetPlayer(e.getEntity().getUUID());
        if (e.getEntity() instanceof ServerPlayer p) LiveRelay.end(p);
        LiveRelay.forget(e.getEntity().getUUID());
        com.fimkov.witchsatelier.windowway.FarView.forget(e.getEntity().getUUID());
        com.fimkov.witchsatelier.windowway.FarHands.forget(e.getEntity().getUUID());
    }

    private static void onStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent e) {
        for (ServerLevel level : e.getServer().getAllLevels()) {
            WorldGlyphs.tick(level);
            GlyphService.shutdown(level);
            WindowwayService.closeAll(level);
            com.fimkov.witchsatelier.spell.CloudBed.clearLevel(level);
            TimedBlocks.restoreAll(level);
            com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(level).flushWear();
        }
        com.fimkov.witchsatelier.glyph.page.DroppedPages.clear();
        com.fimkov.witchsatelier.glyph.page.PageWake.clear();
    }

    private static void onPiston(PistonEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        // conjured blocks stay conjured where they are pushed; a spell keeping one up follows it
        for (net.minecraft.core.BlockPos[] m : TimedBlocks.onPistonMoved(level, e.getPos())) {
            for (var sp : GlyphService.activeSpells(level)) sp.tempMoved(m[0], m[1]);
        }
        GlyphService.onPistonMoved(level, e.getPos());
    }

    private static void onExplosion(ExplosionEvent.Detonate e) {
        var how = e.getExplosion().getBlockInteraction();
        if (how == net.minecraft.world.level.Explosion.BlockInteraction.KEEP || how == net.minecraft.world.level.Explosion.BlockInteraction.TRIGGER_BLOCK) return;
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        GlyphService.onBlocksRemoved(level, List.copyOf(e.getAffectedBlocks()));
        // an explosion builds its own loot without a BlockDropsEvent: conjured blocks are taken out of it and simply
        // vanish, so they drop nothing here either (see onDrops)
        e.getAffectedBlocks().removeIf(pos -> {
            if (!TimedBlocks.isTemporary(level, pos, level.getBlockState(pos))) return false;
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            return true;
        });
    }

    private static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel level) {
            WindowwayService.closeAll(level);
            com.fimkov.witchsatelier.spell.CloudBed.clearLevel(level);
            TimedBlocks.onUnload(level);
            GlyphService.clearLevel(level);
            com.fimkov.witchsatelier.spell.Earthworks.clearLevel(level.dimension());
            WorldGlyphs.clearLevel(level.dimension());
        }
    }
}
