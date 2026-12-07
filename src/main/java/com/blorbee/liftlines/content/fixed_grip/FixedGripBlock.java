package com.blorbee.liftlines.content.fixed_grip;

import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class FixedGripBlock extends Block implements IBE<FixedGripBlockEntity> {
    private static final VoxelShape SHAPE = Shapes.or(
        Block.box(0, 0, 0, 16, 2, 16),
        Block.box(6, 2, 6, 10, 16, 10)
    );

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Block.box(0, 0, 0, 16, 2, 16);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !player.mayBuild())
            return InteractionResult.PASS;
        if (level.isClientSide)
            return InteractionResult.SUCCESS;
        return getBlockEntityOptional(level, pos).filter(FixedGripBlockEntity::tryReattach).isPresent()
            ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    public FixedGripBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<FixedGripBlockEntity> getBlockEntityClass() {
        return FixedGripBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends FixedGripBlockEntity> getBlockEntityType() {
        return CLLBlockEntityTypes.FIXED_GRIP.get();
    }
}
