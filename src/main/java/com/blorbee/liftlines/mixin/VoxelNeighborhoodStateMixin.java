package com.blorbee.liftlines.mixin;

import com.blorbee.liftlines.content.cable_grip.CableGripBlock;
import dev.ryanhcode.sable.physics.chunk.VoxelNeighborhoodState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VoxelNeighborhoodState.class, remap = false)
public abstract class VoxelNeighborhoodStateMixin {
    @Inject(method = "isSolid", at = @At("HEAD"), cancellable = true)
    private static void liftlines$keepAttachedGripMass(BlockGetter level, BlockPos pos, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        // Sable just deletes the grip because it has no collision shape
        if (state.getBlock() instanceof CableGripBlock && state.getValue(CableGripBlock.ATTACHED))
            cir.setReturnValue(true);
    }
}
