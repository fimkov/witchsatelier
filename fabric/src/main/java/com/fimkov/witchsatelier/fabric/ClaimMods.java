package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Fabric has no event for a block placed, so claim mods are asked by their own APIs whether a player may place one: the
 * Common Protection API (Flan, Get Off My Lawn ReServed and others answer through it), FTB Chunks, and Open Parties and
 * Claims. They are reached by name, so none of them is needed to build the mod or to play it.
 */
final class ClaimMods {
    private interface Keeper {
        boolean allows(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) throws ReflectiveOperationException;
    }

    private interface Finder {
        Keeper find() throws ReflectiveOperationException;
    }

    /** Found at the first question, when every mod is loaded. */
    private static List<Keeper> keepers;
    private static boolean failed;

    private ClaimMods() {}

    static synchronized boolean mayPlace(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        if (keepers == null) {
            keepers = new ArrayList<>();
            add("Common Protection API", ClaimMods::commonProtection);
            add("FTB Chunks", ClaimMods::ftbChunks);
            add("Open Parties and Claims", ClaimMods::openParties);
        }
        for (Keeper k : keepers) {
            try {
                if (!k.allows(level, pos, state, player)) return false;
            } catch (ReflectiveOperationException | RuntimeException e) {
                if (!failed) WitchsAtelier.LOGGER.warn("A claim mod did not answer whether a player may draw at {}", pos, e);
                failed = true;
            }
        }
        return true;
    }

    private static void add(String name, Finder finder) {
        try {
            keepers.add(finder.find());
            WitchsAtelier.LOGGER.info("{} is asked before ink is drawn in a claim", name);
        } catch (ClassNotFoundException e) {
            // not installed
        } catch (ReflectiveOperationException | LinkageError e) {
            WitchsAtelier.LOGGER.warn("{} is of a version this mod does not know, so ink does not heed its claims", name, e);
        }
    }

    private static Keeper commonProtection() throws ReflectiveOperationException {
        Method may = Class.forName("eu.pb4.common.protection.api.CommonProtection")
                .getMethod("canPlaceBlock", Level.class, BlockPos.class, GameProfile.class, Player.class);
        return (level, pos, state, player) -> (boolean) may.invoke(null, level, pos, player.getGameProfile(), player);
    }

    private static Keeper ftbChunks() throws ReflectiveOperationException {
        String in = "dev.ftb.mods.ftbchunks.api.";
        Method api = Class.forName(in + "FTBChunksAPI").getMethod("api"), manager = api.getReturnType().getMethod("getManager");
        Class<?> protection = Class.forName(in + "Protection");
        Method prevents = Class.forName(in + "ClaimedChunkManager")
                .getMethod("shouldPreventInteraction", Entity.class, InteractionHand.class, BlockPos.class, protection, Entity.class);
        // what the mod itself asks for a block placed on Fabric
        Object edit = protection.getField("EDIT_AND_INTERACT_BLOCK").get(null);
        // it looks in the level the player is in; beyond a window the claim is looked up there
        Constructor<?> place = Class.forName("dev.ftb.mods.ftblibrary.math.ChunkDimPos").getConstructor(Level.class, BlockPos.class);
        Method chunk = manager.getReturnType().getMethod("getChunk", place.getDeclaringClass()), bypass = manager.getReturnType().getMethod("getBypassProtection", UUID.class);
        Method team = Class.forName(in + "ClaimedChunk").getMethod("getTeamData");
        Method member = team.getReturnType().getMethod("isTeamMember", UUID.class), ally = team.getReturnType().getMethod("isAlly", UUID.class);
        return (level, pos, state, player) -> {
            Object claims = manager.invoke(api.invoke(null));
            if (player.level() == level) return !(boolean) prevents.invoke(claims, player, InteractionHand.MAIN_HAND, pos, edit, null);
            Object claim = chunk.invoke(claims, place.newInstance(level, pos));
            UUID id = player.getUUID();
            if (claim == null || (boolean) bypass.invoke(claims, id)) return true;
            Object owners = team.invoke(claim);
            return (boolean) member.invoke(owners, id) || (boolean) ally.invoke(owners, id);
        };
    }

    private static Keeper openParties() throws ReflectiveOperationException {
        Class<?> api = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI");
        Method of = api.getMethod("get", MinecraftServer.class), protection = api.getMethod("getChunkProtection");
        Method prevents = Class.forName("xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI")
                .getMethod("onEntityPlaceBlock", BlockState.class, Entity.class, ServerLevel.class, BlockPos.class);
        return (level, pos, state, player) -> !(boolean) prevents.invoke(protection.invoke(of.invoke(null, level.getServer())), state, player, level, pos);
    }
}
