package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.content.cable.CableWheel;
import com.blorbee.liftlines.content.cable.CableShearing;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class CableWheelBlock extends RotatedPillarKineticBlock implements IBE<CableWheelBlockEntity>, CableWheel {
    private final double cableRadius;
    private final int footprintRadius;
    private final double loadStressMultiplier;

    public CableWheelBlock(Properties properties) {
        this(properties, 2.10, 1, 1.0);
    }

    public CableWheelBlock(Properties properties, double cableRadius, int footprintRadius, double loadStressMultiplier) {
        super(properties);
        this.cableRadius = cableRadius;
        this.footprintRadius = footprintRadius;
        this.loadStressMultiplier = loadStressMultiplier;
    }

    public double getCableRadius() {
        return cableRadius;
    }

    public int getFootprintRadius() {
        return footprintRadius;
    }

    public double getLoadStressMultiplier() {
        return loadStressMultiplier;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        for (int x = -footprintRadius; x <= footprintRadius; x++) for (int z = -footprintRadius; z <= footprintRadius; z++) {
            if (x == 0 && z == 0)
                continue;
            if (!level.getBlockState(pos.offset(x, 0, z)).canBeReplaced())
                return null;
        }
        return defaultBlockState().setValue(AXIS, Direction.Axis.Y);
    }

    @Override
    public @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        return state;
    }
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }
    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.Y;
    }
    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return Direction.Axis.Y;
    }
    @Override
    public boolean canConnectCable(Level level, BlockPos pos, BlockState state) {
        return state.getValue(AXIS) == Direction.Axis.Y;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide && !oldState.is(state.getBlock()))
            level.scheduleTick(pos, this, 1);
    }

    BlockState partAt(BlockPos center, BlockPos pos) {
        int x = pos.getX() - center.getX();
        int z = pos.getZ() - center.getZ();
        if (Math.abs(x) > footprintRadius || Math.abs(z) > footprintRadius || x == 0 && z == 0)
            return Blocks.AIR.defaultBlockState();

        int offset = footprintRadius == 1 ? 1 : 3;
        return (footprintRadius == 1 ? CLLBlocks.CABLE_WHEEL_PART : CLLBlocks.LARGE_CABLE_WHEEL_PART).getDefaultState()
            .setValue(CableWheelPartBlock.OFFSET_X, x + offset)
            .setValue(CableWheelPartBlock.OFFSET_Z, z + offset);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (footprintRadius == 2) {
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                if (Math.abs(x) != 3 && Math.abs(z) != 3)
                    continue;
                BlockPos partPos = pos.offset(x, 0, z);
                BlockState part = level.getBlockState(partPos);
                if (part.getBlock() instanceof CableWheelPartBlock && CableWheelPartBlock.getWheelPos(partPos, part).equals(pos))
                    level.removeBlock(partPos, false);
            }
        }

        for (int x = -footprintRadius; x <= footprintRadius; x++) {
            for (int z = -footprintRadius; z <= footprintRadius; z++) {
                if (x == 0 && z == 0)
                    continue;

                BlockPos partPos = pos.offset(x, 0, z);
                BlockState part = partAt(pos, partPos);

                if (level.getBlockState(partPos).equals(part))
                    continue;

                if (!level.getBlockState(partPos).canBeReplaced()) {
                    level.destroyBlock(pos, true);
                    return;
                }
                level.setBlockAndUpdate(partPos, part);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableShearing.use(level, pos, player, hand, stack);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CableWheelBlockEntity wheel)
            wheel.disconnect(pos);
        super.onRemove(state, level, pos, newState, moving);

        if (!moving && !level.isClientSide && !state.is(newState.getBlock())) {
            for (int x = -footprintRadius; x <= footprintRadius; x++) {
                for (int z = -footprintRadius; z <= footprintRadius; z++) {
                    if (x == 0 && z == 0)
                        continue;

                    BlockPos partPos = pos.offset(x, 0, z);
                    BlockState part = level.getBlockState(partPos);
                    if (part.getBlock() instanceof CableWheelPartBlock && CableWheelPartBlock.getWheelPos(partPos, part).equals(pos))
                        level.removeBlock(partPos, false);
                }
            }
        }
    }

    @Override
    public Class<CableWheelBlockEntity> getBlockEntityClass() {
        return CableWheelBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CableWheelBlockEntity> getBlockEntityType() {
        return CLLBlockEntityTypes.CABLE_WHEEL.get();
    }
}
