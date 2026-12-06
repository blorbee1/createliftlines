package com.blorbee.liftlines.content.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class CableItem extends Item {
    private static final String SELECTION = "LiftLinesWheel";

    public CableItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (level.getBlockState(pos).getBlock() instanceof CableWheelPartBlock)
            pos = CableWheelPartBlock.getWheelPos(pos, level.getBlockState(pos));
        if (!CableWheel.canConnect(level, pos))
            return InteractionResult.PASS;
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        ItemStack stack = context.getItemInHand();
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String dimension = level.dimension().location().toString();

        if (!data.contains(SELECTION) || !dimension.equals(data.getCompound(SELECTION).getString("dimension"))) {
            CompoundTag selection = new CompoundTag();
            selection.putLong("pos", pos.asLong());
            selection.putString("dimension", dimension);

            data.put(SELECTION, selection);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.literal("First cable wheel selected."), true);
            return InteractionResult.CONSUME;
        }

        BlockPos start = BlockPos.of(data.getCompound(SELECTION).getLong("pos"));
        if (!level.isLoaded(start) || !CableWheel.canConnect(level, start)) {
            data.remove(SELECTION);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));

            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.literal("First wheel is unavailable. Select it again."), true);
            return InteractionResult.CONSUME;
        }

        if (start.equals(pos)) {
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.literal("Select a different wheel."), true);
            return InteractionResult.CONSUME;
        }

        if (
            !(level.getBlockEntity(start) instanceof CableWheelBlockEntity first) ||
                !(level.getBlockEntity(pos) instanceof CableWheelBlockEntity second) ||
                !first.connect(second, BuiltInRegistries.ITEM.getKey(this).toString())
        ) {
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.literal("Cannot connect these cable wheels."), true);
            return InteractionResult.CONSUME;
        }

        data.remove(SELECTION);
        if (data.isEmpty())
            stack.remove(DataComponents.CUSTOM_DATA);
        else
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));

        if (context.getPlayer() != null) {
            context.getPlayer().displayClientMessage(Component.literal("Cable connected."), true);
            if (!context.getPlayer().getAbilities().instabuild)
                stack.shrink(1);
        }

        return InteractionResult.CONSUME;
    }
}




