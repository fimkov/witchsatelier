package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever floats out of a labyrinth that comes down passes through what is no longer there to be seen. */
@Mixin(Player.class)
public abstract class PlayerAloftMixin {
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void witchsatelier$aloft(CallbackInfo ci) {
        Player me = (Player) (Object) this;
        if (LabyrinthEnd.aloft(me)) {
            me.noPhysics = true;
            me.setOnGround(false);
        }
    }
}
