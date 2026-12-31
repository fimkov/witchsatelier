package com.fimkov.witchsatelier.world.kalhn;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** What the town remembers of those who died, saved and loaded. */
public final class KalhnGoneCheck {
    private KalhnGoneCheck() {}

    /** What is wrong with it, or null. */
    public static String run(ServerLevel l) {
        CompoundTag place = new CompoundTag();
        place.putInt("Shop", 3);
        KalhnPlace.Data d = new KalhnPlace.Data();
        d.gone.add(new KalhnPlace.Gone(place, l.getDayTime() + 72000, l.getGameTime() + 72000));
        d.gone.add(new KalhnPlace.Gone(place, l.getDayTime() - 5, l.getGameTime() + 72000));
        KalhnPlace.Data e = KalhnPlace.Data.load(d.save(new CompoundTag(), l.registryAccess()), l.registryAccess());
        if (!e.gone.equals(d.gone)) return "forgotten: " + e.gone;
        if (e.gone.get(0).due(l) >= 0) return "too early";
        // nights that are slept through count
        return e.gone.get(1).due(l) < 0 ? "too late" : null;
    }
}
