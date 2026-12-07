package com.blorbee.liftlines.content.tower_sheave;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.cable.CableShearing;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class TowerSheaveBlock extends Block implements IBE<TowerSheaveBlockEntity> {
    public TowerSheaveBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableShearing.use(level, pos, player, hand, stack);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave) {
            BlockPos owner = sheave.getOwner();
            if (
                owner != null && level.isLoaded(owner)
                && level.getBlockEntity(owner) instanceof CableWheelBlockEntity wheel
                && sheave.belongsTo(wheel.getCableId())
            )
                wheel.disconnect(pos);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public Class<TowerSheaveBlockEntity> getBlockEntityClass() {
        return TowerSheaveBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends TowerSheaveBlockEntity> getBlockEntityType() {
        return CLLBlockEntityTypes.TOWER_SHEAVE.get();
    }
}
