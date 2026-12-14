package com.blorbee.liftlines.content.cable_grip;

import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class CableGripBlock extends Block implements IBE<CableGripBlockEntity>, IWrenchable {
    public static final BooleanProperty ATTACHED = BooleanProperty.create("attached");
    private static final VoxelShape SHAPE = Shapes.or(
        Block.box(1.2, 0, 0, 14.8, 4.2, 16),
        Block.box(0, 4.2, 5.5, 4.6, 9.2, 10.5),
        Block.box(0, 9.2, 5.5, 6.3, 11.6, 10.5),
        Block.box(2.7, 11.6, 4.8, 11, 16, 11.2)
    );

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(ATTACHED) ? Shapes.empty() : SHAPE;
    }

    public CableGripBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ATTACHED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ATTACHED);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public Class<CableGripBlockEntity> getBlockEntityClass() {
        return CableGripBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CableGripBlockEntity> getBlockEntityType() {
        return CLLBlockEntityTypes.CABLE_GRIP.get();
    }
}
