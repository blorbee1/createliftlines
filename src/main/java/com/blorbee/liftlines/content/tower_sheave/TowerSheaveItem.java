package com.blorbee.liftlines.content.tower_sheave;

import com.blorbee.liftlines.registry.CLLBlocks;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.Predicate;

public class TowerSheaveItem extends BlockItem {
    private static final int PLACEMENT_HELPER = PlacementHelpers.register(new SheavePlacementHelper());

    public TowerSheaveItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        IPlacementHelper helper = PlacementHelpers.get(PLACEMENT_HELPER);
        if (player != null && !player.isShiftKeyDown() && player.mayBuild() && helper.matchesState(state)) {
            BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, true);
            return helper.getOffset(player, level, state, pos, hit).placeInWorld(level, this, player, context.getHand(), hit).result();
        }
        return super.onItemUseFirst(stack, context);
    }

    private static class SheavePlacementHelper implements IPlacementHelper {
        @Override
        public Predicate<ItemStack> getItemPredicate() {
            return CLLBlocks.TOWER_SHEAVE::isIn;
        }

        @Override
        public Predicate<BlockState> getStatePredicate() {
            return CLLBlocks.TOWER_SHEAVE::has;
        }

        @Override
        public PlacementOffset getOffset(Player player, Level level, BlockState state, BlockPos pos, BlockHitResult hit) {
            Direction.Axis axle = state.getValue(TowerSheaveBlock.AXIS);
            int range = AllConfigs.server().equipment.placementAssistRange.get();

            for (Direction direction : IPlacementHelper.orderedByDistance(pos, hit.getLocation(),
                side -> side.getAxis().isHorizontal() && side.getAxis() != axle)) {
                for (int distance = 1; distance <= range; distance++) {
                    BlockPos target = pos.relative(direction, distance);
                    if (!level.isLoaded(target))
                        break;

                    BlockState existing = level.getBlockState(target);
                    if (existing.is(state.getBlock()) && existing.getValue(TowerSheaveBlock.AXIS) == axle)
                        continue;
                    if (existing.canBeReplaced())
                        return PlacementOffset.success(target, placed -> placed.setValue(TowerSheaveBlock.AXIS, axle));

                    break;
                }
            }

            return PlacementOffset.fail();
        }
    }
}
