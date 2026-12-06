package com.blorbee.liftlines.content.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public interface CableWheel {
    boolean canConnectCable(Level level, BlockPos pos, BlockState state);

    static boolean canConnect(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof CableWheel wheel && wheel.canConnectCable(level, pos, state);
    }
}

