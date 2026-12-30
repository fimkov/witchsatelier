package com.fimkov.witchsatelier.fabric.hook;

import com.fimkov.witchsatelier.entity.DragonPart;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The boxes of the labyrinth's dragon, found where the game finds those of its own. */
public final class DragonBoxes {
    private DragonBoxes() {}

    public static @Nullable Entity byId(List<? extends LabyrinthDragonEntity> dragons, int id) {
        for (LabyrinthDragonEntity d : dragons) for (DragonPart p : d.getParts()) if (p.getId() == id) return p;
        return null;
    }
}
