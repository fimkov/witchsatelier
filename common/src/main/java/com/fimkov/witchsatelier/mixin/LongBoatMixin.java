package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.entity.FerryEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The ferry is found at its ends too, by whoever walks on it and whoever points at it (see {@link FerryEntity#at}). */
@Mixin(Level.class)
public abstract class LongBoatMixin {
    @Inject(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void witchsatelier$boats(Entity except, AABB box, Predicate<? super Entity> which, CallbackInfoReturnable<List<Entity>> cir) {
        List<FerryEntity> boats = FerryEntity.at((Level) (Object) this, box);
        if (boats.isEmpty()) return;
        List<Entity> all = null;
        for (FerryEntity f : boats) if (f != except && !cir.getReturnValue().contains(f) && which.test(f)) {
            if (all == null) all = new ArrayList<>(cir.getReturnValue());
            all.add(f);
        }
        if (all != null) cir.setReturnValue(all);
    }
}
