package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public final class CableShearing {
    public static ItemInteractionResult use(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack) {
        if (!stack.is(Items.SHEARS) || !player.mayBuild())
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        CableWheelBlockEntity wheel = null;
        if (level.getBlockEntity(pos) instanceof CableWheelBlockEntity candidate && candidate.isLinked()) {
            wheel = candidate;
        } else if (level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave && sheave.getOwner() != null) {
            BlockPos owner = sheave.getOwner();
            if (!level.isLoaded(owner)) {
                if (!level.isClientSide)
                    player.displayClientMessage(Component.translatable("liftlines.cable.error.wheel_unloaded").withStyle(ChatFormatting.RED), true);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }

            if (level.getBlockEntity(owner) instanceof CableWheelBlockEntity candidate && sheave.belongsTo(candidate.getCableId()))
                wheel = candidate;
        }
        if (wheel == null)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        if (!level.isClientSide) {
            wheel.disconnect(pos);
            level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
            if (!player.getAbilities().instabuild)
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
