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
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class TowerSheaveBlock extends Block implements IBE<TowerSheaveBlockEntity>, IWrenchable {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    private static final VoxelShape[] X_SHAPES = shapes(Direction.Axis.X);
    private static final VoxelShape[] Z_SHAPES = shapes(Direction.Axis.Z);

    private static VoxelShape[] shapes(Direction.Axis axis) {
        boolean x = axis == Direction.Axis.X;
        VoxelShape rollers = x ? box(5, 4, 0, 11, 12, 16) : box(0, 4, 5, 16, 12, 11);
        VoxelShape negative = x ? box(0, 6, 2, 5, 10, 14) : box(2, 6, 0, 14, 10, 5);
        VoxelShape positive = x ? box(11, 6, 2, 16, 10, 14) : box(2, 6, 11, 14, 10, 16);
        return new VoxelShape[] {rollers, Shapes.or(rollers, negative), Shapes.or(rollers, positive),
            Shapes.or(rollers, negative, positive)};
    }

    static int bearings(BlockGetter level, BlockPos pos, Direction.Axis axis) {
        Direction side = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        int mask = 0;
        if (hasSupport(level, pos.relative(side.getOpposite())))
            mask |= 1;
        if (hasSupport(level, pos.relative(side)))
            mask |= 2;
        return mask;
    }

    private static boolean hasSupport(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !state.canBeReplaced();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction.Axis axis = state.getValue(AXIS);
        return (axis == Direction.Axis.X ? X_SHAPES : Z_SHAPES)[bearings(level, pos, axis)];
    }

    public TowerSheaveBlock(Properties properties) {
        super(properties.dynamicShape());
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction.Axis axle = context.getClickedFace().getAxis();
        if (axle.isVertical())
            axle = context.getHorizontalDirection().getAxis();
        return defaultBlockState().setValue(AXIS, axle);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide && !oldState.is(state.getBlock()))
            level.scheduleTick(pos, this, 1);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!(level.getBlockEntity(pos.relative(direction)) instanceof TowerSheaveBlockEntity adjacent))
                continue;

            CableWheelBlockEntity wheel = adjacent.getOwnerWheel();
            if (wheel != null && adjacent.belongsTo(wheel.getCableId()))
                wheel.refreshSheaveRows();
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableShearing.use(level, pos, player, hand, stack);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave) {
            CableWheelBlockEntity wheel = sheave.getOwnerWheel();
            if (wheel != null && sheave.belongsTo(wheel.getCableId()))
                wheel.removeSheave(pos);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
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
