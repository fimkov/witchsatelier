package xaero.pac.common.server.api;

import net.minecraft.server.MinecraftServer;
import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI;

/** Stands in for the API of that name in the GameTests. */
public class OpenPACServerAPI {
    public static OpenPACServerAPI get(MinecraftServer server) { return new OpenPACServerAPI(); }

    public IChunkProtectionAPI getChunkProtection() { return (state, entity, level, pos) -> com.fimkov.witchsatelier.check.FabricTestLoader.claimed(2, pos); }
}
