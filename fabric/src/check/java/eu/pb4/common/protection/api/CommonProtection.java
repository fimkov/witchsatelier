package eu.pb4.common.protection.api;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Stands in for the API of that name in the GameTests. */
public final class CommonProtection {
    private CommonProtection() {}

    public static boolean canPlaceBlock(Level level, BlockPos pos, GameProfile profile, Player player) { return !com.fimkov.witchsatelier.check.FabricTestLoader.claimed(0, pos); }
}
