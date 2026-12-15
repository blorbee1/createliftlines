package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.content.cable.CableShearing;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult;
import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;

public class CableWheelPartBlock extends Block implements IProxyHoveringInformation, IWrenchable {
    public static final IntegerProperty OFFSET_X = IntegerProperty.create("offset_x", 0, 6);
    public static final IntegerProperty OFFSET_Z = IntegerProperty.create("offset_z", 0, 6);

    private final int offset;

    public CableWheelPartBlock(Properties properties) {
        this(properties, 1);
    }

    public CableWheelPartBlock(Properties properties, int offset) {
        super(properties);
        this.offset = offset;
        registerDefaultState(defaultBlockState().setValue(OFFSET_X, offset).setValue(OFFSET_Z, offset));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OFFSET_X, OFFSET_Z);
    }

    public static BlockPos getWheelPos(BlockPos pos, BlockState state) {
        int offset = ((CableWheelPartBlock) state.getBlock()).offset;
        return pos.offset(offset - state.getValue(OFFSET_X), 0, offset - state.getValue(OFFSET_Z));
    }

    public static CheckResult attachedToWheel(BlockState state, Level level, BlockPos pos, Direction direction) {
        if (direction.getAxis().isVertical())
            return CheckResult.PASS;
        if (!(state.getBlock() instanceof CableWheelPartBlock) && !(state.getBlock() instanceof CableWheelBlock))
            return CheckResult.PASS;

        BlockPos center = state.getBlock() instanceof CableWheelBlock ? pos : getWheelPos(pos, state);
        BlockPos neighbor = pos.relative(direction);
        BlockState adjacent = level.getBlockState(neighbor);
        if (adjacent.getBlock() instanceof CableWheelBlock && neighbor.equals(center))
            return CheckResult.SUCCESS;
        if (adjacent.getBlock() instanceof CableWheelPartBlock && getWheelPos(neighbor, adjacent).equals(center))
            return CheckResult.SUCCESS;
        return CheckResult.PASS;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        BlockPos relative = new BlockPos(state.getValue(OFFSET_X) - offset, 0, state.getValue(OFFSET_Z) - offset).rotate(rotation);
        if (Math.abs(relative.getX()) > offset || Math.abs(relative.getZ()) > offset)
            return state;
        return state.setValue(OFFSET_X, relative.getX() + offset).setValue(OFFSET_Z, relative.getZ() + offset);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!level.isClientSide() && direction.getAxis().isHorizontal())
            level.scheduleTick(pos, this, 1);
        return state;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos center = getWheelPos(pos, state);
        if (!level.isLoaded(center))
            return;

        if (!(level.getBlockState(center).getBlock() instanceof CableWheelBlock wheel) || !wheel.partAt(center, pos).equals(state))
            level.removeBlock(pos, false);
    }

    @Override
    public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
        BlockPos wheel = getWheelPos(pos, state);
        return level.getBlockState(wheel).getBlock() instanceof CableWheelBlock ? wheel : pos;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(level.getBlockState(getWheelPos(pos, state)).getBlock());
    }

    public static class RenderProperties implements IClientBlockExtensions {
        @Override
        public boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine manager) {
            manager.destroy(pos, CLLBlocks.LARGE_CABLE_WHEEL_PART.has(state)
                ? AllBlocks.INDUSTRIAL_IRON_BLOCK.getDefaultState() : Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            return true;
        }

        @Override
        public boolean addHitEffects(BlockState state, Level level, HitResult target, ParticleEngine manager) {
            if (target instanceof BlockHitResult hit) {
                BlockPos wheel = getWheelPos(hit.getBlockPos(), state);
                if (level.getBlockState(wheel).getBlock() instanceof CableWheelBlock)
                    manager.crack(wheel, hit.getDirection());
                return true;
            }
            return false;
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableShearing.use(level, getWheelPos(pos, state), player, hand, stack);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        BlockPos wheelPos = getWheelPos(context.getClickedPos(), state);
        Level level = context.getLevel();
        if (!level.isLoaded(wheelPos) || !(level.getBlockState(wheelPos).getBlock() instanceof CableWheelBlock wheel) || context.getPlayer() == null)
            return InteractionResult.PASS;

        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), wheelPos, false);
        return wheel.onSneakWrenched(level.getBlockState(wheelPos), new UseOnContext(context.getPlayer(), context.getHand(), hit));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.getAbilities().instabuild) {
            BlockPos wheel = getWheelPos(pos, state);
            if (level.getBlockState(wheel).getBlock() instanceof CableWheelBlock)
                level.destroyBlock(wheel, false);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!moving && !level.isClientSide && !state.is(newState.getBlock())) {
            BlockPos wheel = getWheelPos(pos, state);
            if (level.getBlockState(wheel).getBlock() instanceof CableWheelBlock block && block.partAt(wheel, pos).equals(state))
                level.destroyBlock(wheel, true);
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
