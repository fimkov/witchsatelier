package com.fimkov.witchsatelier.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class LevelMixin {
    /** The boxes of the labyrinth's dragon are found with the entities round them, as the game does for its own dragon. */
    @ModifyReturnValue(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"))
    private List<Entity> witchsatelier$parts(List<Entity> found, @Nullable Entity but, AABB box, Predicate<? super Entity> which) {
        List<Entity> all = null;
        for (var d : ((Level) (Object) this).getEntitiesOfClass(com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.class, box.inflate(32), d -> true)) {
            for (Entity p : d.getParts()) {
                if (p == but || !p.getBoundingBox().intersects(box) || !which.test(p)) continue;
                if (all == null) all = new ArrayList<>(found);
                all.add(p);
            }
        }
        return all == null ? found : all;
    }
}
