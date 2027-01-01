package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.compat.AwakeningEmiRecipe;
import com.fimkov.witchsatelier.compat.SableFilm;
import com.fimkov.witchsatelier.platform.Platform;
import dev.emi.emi.api.EmiApi;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** NeoForge's settings screen, Create's machines, EMI's page and Sable's ships in the visual check. */
public final class NeoShots implements LoaderShots {
    @Override
    public List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>(SettingsShots.shots());
        out.addAll(ShipInkShots.shots());
        out.addAll(ShipWindowShots.shots());
        return out;
    }

    @Override
    public void stage(ServerLevel level, BlockPos base) {
        if (Platform.INSTANCE.loaded("create")) PressShots.stage(level, base);
    }

    @Override
    public void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (timer == 20 && now.name().equals("emi_awakening") && Platform.INSTANCE.loaded("emi")) EmiApi.displayRecipeCategory(AwakeningEmiRecipe.CATEGORY);
        if (SettingsShots.owns(now)) SettingsShots.clientTick(mc, now);
    }

    @Override
    public boolean ships() { return Platform.INSTANCE.loaded("sable"); }

    @Override
    public void clearShips(ServerLevel level) { SableFilm.clearShips(level); }

    @Override
    public UnaryOperator<Vec3> assemble(ServerLevel level, BlockPos min, BlockPos max) { return SableFilm.assemble(level, min, max); }

    @Override
    public void drift(ServerLevel level, Vec3 speed) { SableFilm.drift(level, speed); }
}
