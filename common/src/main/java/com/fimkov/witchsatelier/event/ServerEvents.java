package com.fimkov.witchsatelier.event;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Techniques;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.surface.LiveRelay;
import com.fimkov.witchsatelier.util.TimedBlocks;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.fimkov.witchsatelier.worldgen.WorldGlyphs;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import com.fimkov.witchsatelier.platform.event.BlockEvent;
import com.fimkov.witchsatelier.platform.event.ChunkEvent;
import com.fimkov.witchsatelier.platform.event.ExplosionEvent;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import com.fimkov.witchsatelier.platform.event.PistonEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerSetSpawnEvent;
import com.fimkov.witchsatelier.platform.event.ProjectileImpactEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppingEvent;
import com.fimkov.witchsatelier.platform.event.ServerTickEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class ServerEvents {
    private ServerEvents() {}

    public static void register() {
        Events.on(LevelTickEvent.Post.class, ServerEvents::onLevelTick);
        Events.on(PlayerEvent.PlayerLoggedInEvent.class, ServerEvents::onLogin);
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, ServerEvents::onChangeDimension);
        Events.on(PlayerEvent.PlayerRespawnEvent.class, ServerEvents::onRespawn);
        Events.on(EventPriority.LOWEST, BlockEvent.BreakEvent.class, ServerEvents::onBreak);
        Events.on(ServerStoppingEvent.class, ServerEvents::onStopping);
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, ServerEvents::onLogout);
        Events.on(ExplosionEvent.Detonate.class, ServerEvents::onExplosion);
        Events.on(PistonEvent.Post.class, ServerEvents::onPiston);
        Events.on(LevelEvent.Unload.class, ServerEvents::onLevelUnload);
        Events.on(BlockDropsEvent.class, ServerEvents::onDrops);
        Events.on(LevelEvent.Load.class, e -> { if (e.getLevel() instanceof ServerLevel level) TimedBlocks.onLoad(level); });
        Events.on(ChunkEvent.Load.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) TimedBlocks.onChunkLoad(level, e.getChunk().getPos());
        });
        // a cloud lasts no longer than its ink: sleeping on one leaves the sleeper's bed their home
        Events.on(PlayerSetSpawnEvent.class, e -> {
            if (!e.isForced() && e.getNewSpawn() != null && e.getEntity().level().dimension() == e.getSpawnLevel()
                    && e.getEntity().level().getBlockState(e.getNewSpawn()).is(com.fimkov.witchsatelier.registry.ModBlocks.CLOUD.get())) e.setCanceled(true);
        });
        com.fimkov.witchsatelier.glyph.page.DrawingPoses.register();
        // on both sides: a client's own arrows fly on into a window too
        Events.on(ProjectileImpactEvent.class, com.fimkov.witchsatelier.windowway.ThrownThrough::onImpact);
        Events.on(ServerTickEvent.Post.class, e -> com.fimkov.witchsatelier.windowway.FarView.tick(e.getServer()));
        Events.on(ServerTickEvent.Post.class, e -> com.fimkov.witchsatelier.windowway.FarHands.tick(e.getServer()));
        Events.on(ServerTickEvent.Post.class, e -> com.fimkov.witchsatelier.windowway.MobsSeeThrough.tick(e.getServer()));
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
    private static void onDrops(BlockDropsEvent e) {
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

    private static void onStopping(ServerStoppingEvent e) {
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
