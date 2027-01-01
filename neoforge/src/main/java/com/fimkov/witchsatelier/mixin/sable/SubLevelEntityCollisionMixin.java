package com.fimkov.witchsatelier.mixin.sable;

import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sable asks a ship's blocks for their shape without saying who runs into them. The stand-ins of a window's wall are a
 * hole from in front and a wall from behind, and so are told.
 */
@Mixin(value = SubLevelEntityCollision.class, remap = false)
public abstract class SubLevelEntityCollisionMixin {
    @Unique
    private static final ThreadLocal<Entity> witchsatelier$mover = new ThreadLocal<>();

    @WrapMethod(method = "collide")
    private static SubLevelEntityCollision.CollisionInfo witchsatelier$who(Entity entity, Vec3 motion, Vec3 velocity, LevelReusedVectors sink,
                                                                          Operation<SubLevelEntityCollision.CollisionInfo> original) {
        witchsatelier$mover.set(entity);
        try {
            return original.call(entity, motion, velocity, sink);
        } finally {
            witchsatelier$mover.remove();
        }
    }

    @WrapOperation(method = {"getSubLevelEntityCollisionShape", "hasCollision"}, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private static VoxelShape witchsatelier$window(BlockState state, BlockGetter level, BlockPos pos, Operation<VoxelShape> original) {
        Entity who = state.getBlock() instanceof WindowwayGapBlock ? witchsatelier$mover.get() : null;
        return who == null ? original.call(state, level, pos) : state.getCollisionShape(level, pos, CollisionContext.of(who));
    }
}
